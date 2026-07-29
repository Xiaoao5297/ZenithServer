package com.xiaoao5297.zenith_server.activity;

public class FrpConfig
{
	public String name;
	public String filename;
	public String content;
	public long createdTime;

	public FrpConfig(String name,String filename,String content,long createdTime)
	{
		this.name=name;
		this.filename=filename;
		this.content=content;
		this.createdTime=createdTime;
	}
}
